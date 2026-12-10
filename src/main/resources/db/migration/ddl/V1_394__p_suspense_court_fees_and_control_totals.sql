CREATE OR REPLACE PROCEDURE p_suspense_court_fees_and_control_totals(
pi_suspense_item_id      suspense_items.suspense_item_id%TYPE,
pi_suspense_item_version suspense_items.version_number%TYPE,
pi_repayment_amount      suspense_transactions.amount%TYPE)
LANGUAGE 'plpgsql'
AS $procedure$
/** 

 * OPAL Program 

 * 

 * MODULE      : p_suspense_court_fees_and_control_totals

 * 

 * DESCRIPTION : p_suspense_court_fees_and_control_totals is called by the mid-tier backend to record Court Fee changes. 
 *                Where the suspense item resulted from a court-fee payment, 
 *                it updates the associated court-fee receipt record(s). and also initiates relevant Control Totals record maintenance.

 * 

 * PARAMETERS  : pi_suspense_item_id       - is the ID of the suspense item record from which the repayment is being made.

 *               pi_suspense_item_version  - is the suspense_items.version_number of the suspense item passed in.

 *               pi_repayment_amount       - is the amount entered to be repaid to the third-party creditor.

 * VERSION HISTORY: 

 * 

 * Date        Author      Version  Nature of Change 

 * 23/11/2026  S Akinkugbe   1.0     1.0  PO-10796 Initial implementation - Create p_suspense_court_fees_and_control_totals
 * 07/12/2026  I Chandio     1.1     PO-10796 QA fix: associate CT item 82 with latest matching RP transaction
 *                                 

 **/ 

DECLARE
r_court_fee_recvd             record;
v_business_unit_id            business_units.business_unit_id%TYPE;
v_court_fee_id                suspense_items.court_fee_id%TYPE;
v_suspense_transaction_id     court_fees_received.suspense_transaction_id%TYPE;
v_repayment_transaction_id    suspense_transactions.suspense_transaction_id%TYPE;
v_overpayment_amt             court_fees.amount%TYPE;
v_number_of_items             court_fees_received.number_of_items%TYPE;
v_suspense_item_bal           suspense_transactions.amount%TYPE:=0;
v_court_fees_recvd_amount     court_fees.amount%TYPE:= NULL;
v_item_amounts                control_total_item_amount_type[];
v_numbers_of_fees_rem         smallint;
c_associated_record_type      CONSTANT t_associated_record_type_enum:='suspense_transactions';
v_pg_exception_detail         text;
v_rows_updated                INTEGER;
BEGIN
     -------------------------------------------------------------------- 

        -- Step 1: Validate all input parameters. 

     --------------------------------------------------------------------
     IF pi_suspense_item_id IS NULL THEN
       RAISE EXCEPTION 'Suspense Item ID cannot be null' 
        USING ERRCODE= 'P5001',
         DETAIL='p_suspense_court_fees_and_control_totals: pi_suspense_item_id';
     END IF;
     
     IF pi_suspense_item_version IS NULL THEN
       RAISE EXCEPTION 'Suspense Item Version cannot be null' 
        USING ERRCODE= 'P5002',
         DETAIL='p_suspense_court_fees_and_control_totals: pi_suspense_item_version';
     END IF;
      
     IF pi_repayment_amount IS NULL THEN
       RAISE EXCEPTION 'Repayment amount cannot be null' 
        USING ERRCODE= 'P5003',
         DETAIL='p_suspense_court_fees_and_control_totals: pi_repayment_amount';
     END IF;
      
     -------------------------------------------------------------------- 

        -- Step 2: Retrieve and check Court Fee Received record(s) and Court Fees cost details

     --------------------------------------------------------------------
     SELECT si.court_fee_id,cf.business_unit_id 
         INTO v_court_fee_id,v_business_unit_id
      FROM court_fees cf
       JOIN suspense_items si ON si.court_fee_id=cf.court_fee_id
	   JOIN suspense_transactions st ON st.suspense_item_id= si.suspense_item_id
	   JOIN court_fees_received cr  ON cr.suspense_transaction_id=st.suspense_transaction_id
	  WHERE si.suspense_item_id=pi_suspense_item_id
	  AND si.court_fee_id IS NOT NULL;
	 -------------------------------------------------------------------- 

        -- Step 3: Check if record was found

     --------------------------------------------------------------------	
	   IF FOUND THEN	
	   
	    -------------------------------------------------------------------- 

        -- Step 4: calculate suspense item balance

        --------------------------------------------------------------------	   
		  --calculate suspense item balance
		  SELECT COALESCE(SUM(st.amount),0) INTO v_suspense_item_bal  
			   FROM suspense_transactions st
			   JOIN suspense_items si ON st.suspense_item_id=si.suspense_item_id
			   WHERE si.suspense_item_id=pi_suspense_item_id;
			   
			 -------------------------------------------------------------------- 

             -- Step 5: Loop through court fee received records per item

             --------------------------------------------------------------------	  		
			FOR r_court_fee_recvd IN (SELECT cr.suspense_transaction_id,  
											cr.court_fee_id,  
											cr.business_unit_id,  
											cr.overpayment,  
											cr.number_of_items,                     
									        cf.amount AS court_fee_amt
									  	  FROM suspense_transactions st
									  	  LEFT JOIN court_fees_received cr
									  	  	ON cr.suspense_transaction_id=st.suspense_transaction_id
									  	  LEFT JOIN court_fees cf 
									  	    ON cr.court_fee_id=cf.court_fee_id									  	
								          WHERE st.suspense_item_id=pi_suspense_item_id
								            AND cr.court_fee_id=v_court_fee_id)
			 LOOP
			   
				v_suspense_transaction_id:=	r_court_fee_recvd.suspense_transaction_id;
				v_court_fee_id:=	 r_court_fee_recvd.court_fee_id;
				v_business_unit_id:= r_court_fee_recvd.business_unit_id;
				v_number_of_items:=	r_court_fee_recvd.number_of_items;
				v_court_fees_recvd_amount:=	r_court_fee_recvd.court_fee_amt;
				
				-------------------------------------------------------------------- 

                -- Step 6: calculate numbers of fees remaining for payment and overpayment amount

                --------------------------------------------------------------------
				
				v_numbers_of_fees_rem:=	FLOOR(v_suspense_item_bal/v_court_fees_recvd_amount);
				v_overpayment_amt:= v_suspense_item_bal%v_court_fees_recvd_amount;
				
				------------------------------------------------------------------------------------------------ 

                -- Step 7: Check if numbers of fees remaining is greater than 0 and update court fees received

                ------------------------------------------------------------------------------------------------				
				IF  v_numbers_of_fees_rem > 0  THEN
				  
				      UPDATE court_fees_received cr
				      SET number_of_items= v_numbers_of_fees_rem
                       FROM  suspense_transactions st
                       JOIN suspense_items si ON (si.suspense_item_id=st.suspense_item_id 
                                                  AND si.suspense_item_id=pi_suspense_item_id)
				      WHERE cr.suspense_transaction_id=st.suspense_transaction_id
				      AND cr.business_unit_id= v_business_unit_id
				      AND cr.court_fee_id= v_court_fee_id
				      AND NOT cr.overpayment;
				   
				      GET DIAGNOSTICS  v_rows_updated = ROW_COUNT;
				------------------------------------------------------------------------------------------------ 

                -- Step 8: raise exception if no record was updated

                ------------------------------------------------------------------------------------------------				
				    IF v_rows_updated=0 OR v_rows_updated > 1 THEN
				     RAISE EXCEPTION 'No court fee received or more than 1 record for court_fee_id: % found',v_court_fee_id
				     USING ERRCODE='P5004',
				     DETAIL='p_suspense_court_fees_and_control_totals: No court_fee_received or more than 1 record found';
				    END IF;				
				END IF; 				
				----------------------------------------------------------------------------------------------------------- 

                -- Step 9: Check and delete if numbers of fees remaining is zero and court fee received overpayment is FALSE 

                ------------------------------------------------------------------------------------------------------------
				IF  v_numbers_of_fees_rem = 0  THEN
				  IF EXISTS (SELECT 1 
                              FROM court_fees_received cr
                                JOIN suspense_transactions st ON st.suspense_transaction_id=cr.suspense_transaction_id
                                 JOIN suspense_items si ON (si.suspense_item_id=st.suspense_item_id	 
                                                            AND si.suspense_item_id= pi_suspense_item_id)
                              WHERE cr.business_unit_id=v_business_unit_id
		                      AND cr.court_fee_id=v_court_fee_id
		                      AND NOT cr.overpayment LIMIT 1) THEN
		                      
		                DELETE FROM 
                           court_fees_received cr
                        USING suspense_transactions st,suspense_items si
                        WHERE st.suspense_transaction_id=cr.suspense_transaction_id
                         AND si.suspense_item_id=st.suspense_item_id	 
                         AND si.suspense_item_id= pi_suspense_item_id
                         AND cr.business_unit_id= v_business_unit_id
		                 AND cr.court_fee_id= v_court_fee_id
				         AND NOT overpayment;

                        			       
				  END IF;
				END IF; 
				----------------------------------------------------------------------------------------------------- 

                -- Step 10: Check and delete if overpayment amount is zero and court fee received overpayment is TRUE 

                -----------------------------------------------------------------------------------------------------
				IF v_overpayment_amt=0 THEN
				 IF EXISTS (SELECT 1 
                              FROM court_fees_received cr
                                JOIN suspense_transactions st ON st.suspense_transaction_id=cr.suspense_transaction_id
                                 JOIN suspense_items si ON (si.suspense_item_id=st.suspense_item_id	 
                                                            AND si.suspense_item_id= pi_suspense_item_id)
                              WHERE cr.business_unit_id=v_business_unit_id
		                      AND cr.court_fee_id=v_court_fee_id
		                      AND cr.overpayment LIMIT 1) THEN

				       DELETE FROM 
                           court_fees_received cr
                        USING suspense_transactions st,suspense_items si
                        WHERE st.suspense_transaction_id=cr.suspense_transaction_id
                         AND si.suspense_item_id=st.suspense_item_id	 
                         AND si.suspense_item_id= pi_suspense_item_id
                         AND cr.business_unit_id= v_business_unit_id
		                 AND cr.court_fee_id= v_court_fee_id
					     AND overpayment;	
				      
				 END IF;				
				END IF;
				----------------------------------------------------------------------------------------------------- 

                -- Step 11: Check and create new court fee received if overpayment amount is greater than
                -- zero and court fee received record with overpayment set to TRUE does not exist

                -----------------------------------------------------------------------------------------------------
				IF v_overpayment_amt > 0  THEN
				 IF NOT EXISTS(SELECT 1 
                              FROM court_fees_received cr
                                JOIN suspense_transactions st ON st.suspense_transaction_id=cr.suspense_transaction_id
                                 JOIN suspense_items si ON (si.suspense_item_id=st.suspense_item_id	 
                                                            AND si.suspense_item_id= pi_suspense_item_id)
                              WHERE cr.business_unit_id=v_business_unit_id
		                      AND cr.court_fee_id=v_court_fee_id
		                      AND cr.overpayment LIMIT 1) THEN
				                 
				      
				            SELECT
									suspense_transaction_id,bu.business_unit_id,si.court_fee_id
								INTO v_suspense_transaction_id,v_business_unit_id,v_court_fee_id
								FROM  suspense_transactions st
									JOIN suspense_items si ON st.suspense_item_id = si.suspense_item_id
									JOIN suspense_accounts sa ON sa.suspense_account_id = si.suspense_account_id
									JOIN business_units bu  ON bu.business_unit_id = sa.business_unit_id
								WHERE si.suspense_item_id = pi_suspense_item_id
								AND st.transaction_type = 'RP'::t_suspense_transaction_type_enum
								AND amount = -pi_repayment_amount
								ORDER BY
									suspense_transaction_id desc
								LIMIT 1;
								
						     INSERT INTO court_fees_received(court_fee_received_id,
						                                     business_unit_id,
						                                     court_fee_id,
						                                     suspense_transaction_id,
						                                     overpayment,
						                                     number_of_items)
						      VALUES(nextval('court_fee_received_id_seq'),
						             v_business_unit_id,
						             v_court_fee_id,
						             v_suspense_transaction_id,
						             TRUE,
						             0::smallint);
				         
				  END IF;  				        
				 END IF;			
			  END LOOP;			
		    END IF;
		  ----------------------------------------------------------------------------------------------------- 

                -- Step 11: Resolve the latest matching repayment transaction independently
                -- of court_fees_received, which may be absent or linked to the original CF.
          -----------------------------------------------------------------------------------------------------
            SELECT sa.business_unit_id, st.suspense_transaction_id
              INTO v_business_unit_id, v_repayment_transaction_id
              FROM suspense_items si
              JOIN suspense_accounts sa
                ON sa.suspense_account_id = si.suspense_account_id
              JOIN suspense_transactions st
                ON st.suspense_item_id = si.suspense_item_id
             WHERE si.suspense_item_id = pi_suspense_item_id
               AND st.transaction_type = 'RP'::t_suspense_transaction_type_enum
               AND st.amount = -pi_repayment_amount
             ORDER BY st.suspense_transaction_id DESC
             LIMIT 1;

            IF v_repayment_transaction_id IS NULL THEN
                RAISE EXCEPTION 'No matching repayment suspense transaction found for suspense item %',
                    pi_suspense_item_id
                    USING DETAIL = 'p_suspense_court_fees_and_control_totals: latest RP transaction not found for pi_repayment_amount';
            END IF;

          -----------------------------------------------------------------------------------------------------
                -- Step 12: Create CT item 82 and associate it with the repayment (RP) transaction.
          -----------------------------------------------------------------------------------------------------
            v_item_amounts := ARRAY[('CT',82,-pi_repayment_amount)];

            CALL p_adjust_control_totals(
                pi_business_unit_id       => v_business_unit_id,
                pi_item_amounts           => v_item_amounts,
                pi_counter_item_number    => NULL,
                pi_account_count          => NULL,
                pi_associated_record_type => c_associated_record_type,
                pi_associated_record_id   => v_repayment_transaction_id::varchar
            );

         ----------------------------------------------------------------------------------------------------- 

                -- Step 13: Perform concurrency check. Increment version number by 1

          -----------------------------------------------------------------------------------------------------
            UPDATE suspense_items
            SET version_number = version_number + 1
            WHERE suspense_item_id = pi_suspense_item_id
            AND version_number = pi_suspense_item_version;

            GET DIAGNOSTICS v_rows_updated = ROW_COUNT;

            IF v_rows_updated = 0 THEN
                RAISE EXCEPTION 'Some information on this page may be out of date.'
                    USING ERRCODE = 'P5005'
                        , DETAIL = 'p_suspense_court_fees_and_control_totals: Concurrency check failed - version number mismatch';
            END IF;
		  ----------------------------------------------------------------------------------------------------- 
----------------------------------------------------------------------------------------------------- 

 -- Step 14: Handle exceptions

 -----------------------------------------------------------------------------------------------------  
EXCEPTION
   WHEN SQLSTATE 'P5001'OR SQLSTATE 'P5002' OR SQLSTATE 'P5003' OR SQLSTATE 'P5004' OR SQLSTATE 'P5005' THEN 
        --When custom exception just re-raise it so it's not manipulated
        RAISE NOTICE 'Error in p_suspense_court_fees_and_control_totals: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        --Log error and re-raise the exception ensuring the caller has access to the complete exception details.
        GET STACKED DIAGNOSTICS v_pg_exception_detail = PG_EXCEPTION_DETAIL;
        RAISE NOTICE 'Error in p_suspense_court_fees_and_control_totals: % - %', SQLSTATE, SQLERRM;
        RAISE NOTICE 'Error details: %', v_pg_exception_detail;
        RAISE EXCEPTION 'Error in p_suspense_court_fees_and_control_totals: % - %', SQLSTATE, SQLERRM 
            USING DETAIL = v_pg_exception_detail;
END;
$procedure$;